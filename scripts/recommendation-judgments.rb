require "json"

module RecommendationJudgments
  def self.load(path)
    report = JSON.parse(File.read(path))
    report.fetch("queries").transform_values do |query|
      query.fetch("places").transform_values do |judgment|
        grade = judgment.fetch("grade")
        unless grade.nil? || (grade.is_a?(Integer) && (0..2).cover?(grade))
          raise ArgumentError, "Grade must be 0, 1, 2, or null"
        end
        grade
      end
    end
  end

  def self.summarize(rows, judgments)
    reviewed = rows.select { |row| judgments.key?(row.fetch("queryId")) }
    successful = reviewed.select { |row| row.fetch("status") == 200 }
    first_grades = []
    top_grades = []
    by_query = {}

    reviewed.each do |row|
      query_id = row.fetch("queryId")
      results = row.fetch("results")
      grades = results.first(5).map do |place|
        judgments.fetch(query_id).fetch(place.fetch("placeId"), :unjudged)
      end
      first_grades << grades.first unless grades.empty?
      top_grades.concat(grades)
      by_query[query_id] = {
        "status" => row.fetch("status"),
        "top1" => grade_counts(grades.first(1)),
        "top5" => grade_counts(grades)
      }
    end

    {
      "configuredQueries" => judgments.size,
      "successfulQueries" => successful.size,
      "emptyQueries" => successful.count { |row| row.fetch("results").empty? },
      "top1" => grade_counts(first_grades),
      "top5" => grade_counts(top_grades),
      "byQuery" => by_query
    }
  end

  def self.grade_counts(grades)
    {
      "returned" => grades.size,
      "strong" => grades.count(2),
      "plausible" => grades.count(1),
      "poor" => grades.count(0),
      "uncertain" => grades.count(nil),
      "unjudged" => grades.count(:unjudged)
    }
  end
end

if $PROGRAM_NAME == __FILE__
  abort "Usage: ruby #{__FILE__} QUERY_RESULTS.json JUDGMENTS.json" unless ARGV.size == 2

  rows = JSON.parse(File.read(ARGV[0])).fetch("queries")
  judgments = RecommendationJudgments.load(ARGV[1])
  puts JSON.pretty_generate(RecommendationJudgments.summarize(rows, judgments))
end
